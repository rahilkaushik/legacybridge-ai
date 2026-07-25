import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { ApiService, CobolAnalysis } from '../../services/api.service';

@Component({
  selector: 'app-analysis-detail',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './analysis-detail.component.html',
  styleUrls: ['./analysis-detail.component.css']
})
export class AnalysisDetailComponent implements OnInit {
  id = '';
  analysis?: CobolAnalysis;
  parsedStructure: any = null;
  activeTab: 'structure' | 'summary' | 'rules' | 'migration' = 'structure';
  
  isLoadingTab = false;
  tabError = '';
  
  summaryText = '';
  rulesText = '';
  migrationText = '';

  constructor(
    private route: ActivatedRoute,
    private apiService: ApiService
  ) {}

  ngOnInit() {
    this.route.params.subscribe(params => {
      this.id = params['id'];
      if (this.id) {
        this.loadAnalysis();
      }
    });
  }

  loadAnalysis() {
    this.apiService.getAnalysis(this.id).subscribe({
      next: (data) => {
        this.analysis = data;
        try {
          this.parsedStructure = JSON.parse(data.parsedStructureJson);
        } catch (e) {
          console.error('Failed to parse structural JSON', e);
        }
        
        // Cache pre-existing LLM results if present in DB
        if (data.summary) this.summaryText = data.summary;
        if (data.businessRules) this.rulesText = data.businessRules;
        if (data.migrationSuggestions) this.migrationText = data.migrationSuggestions;
      },
      error: (err) => {
        this.tabError = 'Failed to load analysis details. Make sure the backend database is running.';
        console.error(err);
      }
    });
  }

  setActiveTab(tab: 'structure' | 'summary' | 'rules' | 'migration') {
    this.activeTab = tab;
    this.tabError = '';
    
    if (tab === 'summary' && !this.summaryText) {
      this.fetchSummary();
    } else if (tab === 'rules' && !this.rulesText) {
      this.fetchRules();
    } else if (tab === 'migration' && !this.migrationText) {
      this.fetchMigration();
    }
  }

  fetchSummary() {
    this.isLoadingTab = true;
    this.apiService.getSummary(this.id).subscribe({
      next: (res) => {
        this.summaryText = res.summary;
        this.isLoadingTab = false;
      },
      error: (err) => {
        this.tabError = 'Failed to generate program summary. Please check your Gemini API key configuration.';
        this.isLoadingTab = false;
        console.error(err);
      }
    });
  }

  fetchRules() {
    this.isLoadingTab = true;
    this.apiService.getRules(this.id).subscribe({
      next: (res) => {
        this.rulesText = res.rules;
        this.isLoadingTab = false;
      },
      error: (err) => {
        this.tabError = 'Failed to extract business rules. Please check your Gemini API key configuration.';
        this.isLoadingTab = false;
        console.error(err);
      }
    });
  }

  fetchMigration() {
    this.isLoadingTab = true;
    this.apiService.getMigration(this.id).subscribe({
      next: (res) => {
        this.migrationText = res.migration;
        this.isLoadingTab = false;
      },
      error: (err) => {
        this.tabError = 'Failed to generate Java migration suggestions. Please check your Gemini API key configuration.';
        this.isLoadingTab = false;
        console.error(err);
      }
    });
  }

  formatMarkdown(md?: string): string {
    if (!md) return '';
    
    let html = md;
    
    // Replace markdown headers
    html = html.replace(/^### (.*$)/gim, '<h4 class="md-h4">$1</h4>');
    html = html.replace(/^## (.*$)/gim, '<h3 class="md-h3">$1</h3>');
    html = html.replace(/^# (.*$)/gim, '<h2 class="md-h2">$1</h2>');
    
    // Replace bold text
    html = html.replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>');
    html = html.replace(/\*(.*?)\*/g, '<em>$1</em>');
    
    // Replace inline code blocks
    html = html.replace(/`(.*?)`/g, '<code class="md-code">$1</code>');
    
    // Replace multiline code blocks (fenced code blocks)
    html = html.replace(/```(java|json|properties|cobol)?\n([\s\S]*?)\n```/g, '<pre class="md-pre"><code class="md-code-block">$2</code></pre>');
    
    // Replace lists
    html = html.replace(/^\s*-\s+(.*$)/gim, '<li class="md-li">$1</li>');
    html = html.replace(/^\s*\*\s+(.*$)/gim, '<li class="md-li">$1</li>');
    html = html.replace(/^\s*(\d+)\.\s+(.*$)/gim, '<li class="md-li-ord"><span class="ord-num">$1.</span> $2</li>');
    
    // Wrap consecutive list items in <ul> or <ol> tag
    html = html.replace(/(<li class="md-li">[\s\S]*?<\/li>)/g, '<ul class="md-ul">$1</ul>');
    html = html.replace(/(<li class="md-li-ord">[\s\S]*?<\/li>)/g, '<ol class="md-ol">$1</ol>');
    
    // Cleanup nested list tags
    html = html.replace(/<\/ul>\s*<ul class="md-ul">/g, '');
    html = html.replace(/<\/ol>\s*<ol class="md-ol">/g, '');

    // Replace linebreaks with paragraph/br tags
    html = html.split('\n\n').map(p => {
      if (p.trim().startsWith('<h') || p.trim().startsWith('<pre') || p.trim().startsWith('<ul') || p.trim().startsWith('<ol')) {
        return p;
      }
      return `<p class="md-p">${p.replace(/\n/g, '<br>')}</p>`;
    }).join('\n');
    
    return html;
  }
}
